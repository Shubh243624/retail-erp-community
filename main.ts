import { Component } from '@angular/core';
import { bootstrapApplication } from '@angular/platform-browser';
import { FormsModule } from '@angular/forms';
import { DatePipe, CurrencyPipe } from '@angular/common';

type Product = {sku:string;name:string;stock:number};
type Line = {sku:string;quantity:number;unitPaise:number;totalPaise:number};
type Quote = {id:number;reference:string;status:string;totalPaise:number;createdAt:string;lines:Line[]};
type Invoice = {id:number;quoteId:number;reference:string;totalPaise:number;createdAt:string;lines:Line[]};
type DraftLine = {sku:string;quantity:number;unitPrice:number};
type Movement = {id:number;sku:string;kind:string;quantity:number;balance:number;recordedAt:string};

@Component({
 selector:'app-root', standalone:true, imports:[FormsModule,DatePipe,CurrencyPipe],
 template:`
 <header><div class="logo">R<span>Retail ERP Community</span></div>@if(authenticated){<button class="secondary" (click)="logout()" [disabled]="busy">Lock workspace</button>}</header>
 @if(!authenticated){
 <main class="login"><section class="panel"><h1>Unlock local workspace</h1><p>Use the access token you set when starting the API. It stays in memory until you lock or reload the page.</p><form (ngSubmit)="login()"><label>Access token<input type="password" name="token" [(ngModel)]="tokenInput" required autocomplete="off"></label><button [disabled]="busy || !tokenInput">Unlock</button></form>@if(error){<p role="alert" class="notice">{{error}}</p>}</section></main>
 } @else {
 <main>
 <section class="hero"><div><p class="eyebrow">STORE WORKSPACE</p><h1>Inventory overview</h1><p>Track stock receipts and sales in one place.</p></div><button class="secondary" (click)="load()" [disabled]="busy">Refresh</button></section>
 <section class="metrics"><div><small>Products</small><strong>{{products.length}}</strong></div><div><small>Units in stock</small><strong>{{total}}</strong></div><div><small>Low stock (5 or fewer)</small><strong>{{low}}</strong></div></section>
 @if (error) { <p class="notice" role="alert">{{error}}</p> } @if (status) { <p class="success" role="status">{{status}}</p> }
 <div class="forms">
 <section class="panel"><h2>Add product</h2><form (ngSubmit)="add()"><label>SKU<input name="sku" [(ngModel)]="sku" required maxlength="40" placeholder="e.g. MAT-001"></label><label>Product name<input name="name" [(ngModel)]="name" required maxlength="120" placeholder="e.g. Cotton mat"></label><button [disabled]="busy || !sku.trim() || !name.trim()">Add product</button></form></section>
 <section class="panel"><h2>Record stock movement</h2><form (ngSubmit)="move()"><label>Product<select name="product" [(ngModel)]="selected" required><option value="">Choose a product</option>@for(p of products;track p.sku){<option [value]="p.sku">{{p.sku}} · {{p.name}}</option>}</select></label><div class="pair"><label>Movement<select name="kind" [(ngModel)]="kind"><option value="PURCHASE">Purchase / receipt</option><option value="SALE">Sale / issue</option></select></label><label>Quantity<input type="number" min="1" step="1" name="quantity" [(ngModel)]="quantity" required></label></div><button [disabled]="busy || !selected || !validQuantity">Record movement</button></form></section>
 </div>
 <section class="panel"><div class="sectionhead"><h2>Products</h2><input aria-label="Filter products" [(ngModel)]="query" placeholder="Search SKU or name"></div><div class="scroll"><table><thead><tr><th>SKU</th><th>Product</th><th>Stock</th><th>Status</th></tr></thead><tbody>@for(p of filtered;track p.sku){<tr><td>{{p.sku}}</td><td>{{p.name}}</td><td>{{p.stock}}</td><td><span [class.warn]="p.stock<=5">{{p.stock===0?'Out of stock':p.stock<=5?'Low stock':'In stock'}}</span></td></tr>}@empty{<tr><td colspan="4">No matching products.</td></tr>}</tbody></table></div></section>
 <section class="panel"><h2>Recent movements</h2><div class="scroll"><table><thead><tr><th>Date</th><th>SKU</th><th>Type</th><th>Quantity</th><th>Balance</th></tr></thead><tbody>@for(m of movements;track m.id){<tr><td>{{m.recordedAt | date:'medium'}}</td><td>{{m.sku}}</td><td>{{m.kind}}</td><td>{{m.quantity}}</td><td>{{m.balance}}</td></tr>}@empty{<tr><td colspan="5">No stock movements yet.</td></tr>}</tbody></table></div></section>
 <section class="panel"><h2>Create quotation</h2><p>Quotations do not reserve stock. The total is before tax; this is not a GST invoice system.</p>
 <form (ngSubmit)="quote()"><label>Quote reference<input name="reference" [(ngModel)]="reference" required maxlength="120" placeholder="Fictional customer / reference"></label>
 @for(line of draft;track $index;let i=$index){<div class="quote-line"><label>Product<select [name]="'qsku'+i" [(ngModel)]="line.sku" required><option value="">Select SKU</option>@for(p of products;track p.sku){<option [value]="p.sku">{{p.sku}} · {{p.name}}</option>}</select></label><label>Quantity<input [name]="'qty'+i" type="number" min="1" step="1" max="1000000" [(ngModel)]="line.quantity" required></label><label>Unit price (₹)<input [name]="'price'+i" type="number" min="0" step="0.01" max="1000000" [(ngModel)]="line.unitPrice" required></label><button type="button" class="secondary" (click)="removeLine(i)" [disabled]="draft.length===1">Remove</button></div>}
 <div class="sectionhead"><button type="button" class="secondary" (click)="addLine()" [disabled]="draft.length>=50">Add line</button><strong>Total: {{draftTotal / 100 | currency:'INR'}}</strong></div>
 <button [disabled]="busy || !reference.trim() || !validQuote">Save quotation</button></form></section>
 <section class="panel"><h2>Quotations</h2><div class="scroll"><table><thead><tr><th>Quote</th><th>Reference</th><th>Items</th><th>Total</th><th>Status</th><th>Action</th></tr></thead><tbody>@for(q of quotes;track q.id){<tr><td>Q-{{q.id}}</td><td>{{q.reference}}</td><td>{{q.lines.length}}</td><td>{{q.totalPaise / 100 | currency:'INR'}}</td><td>{{q.status}}</td><td><button class="secondary" [disabled]="busy || q.status!=='OPEN'" (click)="chooseConvert(q)">Convert</button></td></tr>}@empty{<tr><td colspan="6">No quotations yet.</td></tr>}</tbody></table></div>
 @if(pendingQuote){<div class="confirm"><p>Convert Q-{{pendingQuote.id}}? This creates one invoice and deducts all selected stock.</p><div class="sectionhead"><button type="button" class="secondary" (click)="pendingQuote=null">Cancel</button><button [disabled]="busy" (click)="convertPending()">Confirm conversion</button></div></div>}</section>
 <section class="panel"><h2>Invoices</h2><div class="scroll"><table><thead><tr><th>Invoice</th><th>Quote</th><th>Reference</th><th>Total (pre-tax)</th><th>Date</th></tr></thead><tbody>@for(i of invoices;track i.id){<tr><td>INV-{{i.id}}</td><td>Q-{{i.quoteId}}</td><td>{{i.reference}}</td><td>{{i.totalPaise / 100 | currency:'INR'}}</td><td>{{i.createdAt|date:'medium'}}</td></tr>}@empty{<tr><td colspan="5">No invoices yet.</td></tr>}</tbody></table></div></section>
 <footer>Community MVP · Single-user, local-only · Not tax-compliant</footer>
 </main> }`
})
class App {
 products:Product[]=[];movements:Movement[]=[];sku='';name='';selected='';kind:'PURCHASE'|'SALE'='PURCHASE';quantity:number|null=1;query='';busy=false;error='';status='';
 token=''; tokenInput=''; authenticated=false; quotes:Quote[]=[]; invoices:Invoice[]=[]; reference=''; draft:DraftLine[]=[{sku:'',quantity:1,unitPrice:0}]; pendingQuote:Quote|null=null;
 get draftTotal(){return this.draft.reduce((sum,l)=>sum+Math.round((Number(l.unitPrice)||0)*100)*(Number(l.quantity)||0),0)}
 get validQuote(){return this.draft.length>0 && new Set(this.draft.map(l=>l.sku)).size===this.draft.length && this.draft.every(l=>l.sku&&Number.isInteger(l.quantity)&&l.quantity>0&&l.quantity<=1000000&&Number.isFinite(l.unitPrice)&&l.unitPrice>=0&&l.unitPrice<=1000000&&Math.abs(l.unitPrice*100-Math.round(l.unitPrice*100))<0.00001)}
 addLine(){this.draft=[...this.draft,{sku:'',quantity:1,unitPrice:0}]}
 removeLine(i:number){this.draft=this.draft.filter((_,j)=>j!==i)}
 quote(){return this.run(async()=>{if(!this.validQuote)throw Error('Enter valid unique SKUs, whole quantities and prices with up to two decimal places');await this.api('quotes',{reference:this.reference,lines:this.draft.map(l=>({sku:l.sku,quantity:l.quantity,unitPaise:Math.round(l.unitPrice*100)}))});this.reference='';this.draft=[{sku:'',quantity:1,unitPrice:0}];await this.fetchData();this.status='Quotation saved.'})}
 chooseConvert(q:Quote){this.pendingQuote=q}
 convertPending(){const id=this.pendingQuote?.id;if(id!==undefined)return this.convert(id);return Promise.resolve()}
 convert(id:number){return this.run(async()=>{await this.api('quotes/'+id+'/convert',{});this.pendingQuote=null;await this.fetchData();this.status='Invoice created; stock updated.'})}
 login(){return this.run(async()=>{this.token=this.tokenInput;try{await this.fetchData();this.authenticated=true;this.tokenInput=''}catch(e){this.token='';throw e}})}
 logout(){this.token='';this.tokenInput='';this.authenticated=false;this.products=[];this.movements=[];this.quotes=[];this.invoices=[];this.pendingQuote=null;this.error='';this.status='';this.sku='';this.name='';this.selected='';this.reference='';this.draft=[{sku:'',quantity:1,unitPrice:0}]}
 get total(){return this.products.reduce((a,p)=>a+p.stock,0)}
 get low(){return this.products.filter(p=>p.stock<=5).length}
 get filtered(){const q=this.query.trim().toLowerCase();return this.products.filter(p=>(p.sku+' '+p.name).toLowerCase().includes(q))}
 get validQuantity(){return Number.isInteger(this.quantity)&&Number(this.quantity)>0&&Number(this.quantity)<=2147483647}

 async api<T>(path:string,body?:unknown):Promise<T>{
  const r=await fetch('/api/'+path,body===undefined?{headers:{'Authorization':'Bearer '+this.token}}:{method:'POST',headers:{'Content-Type':'application/json','Authorization':'Bearer '+this.token},body:JSON.stringify(body)});
  if(!r.ok){if(r.status===401){this.logout()}const p=await r.json().catch(()=>({}));throw Error(p.message||'Request failed ('+r.status+')')}
  return r.json()
 }
 async fetchData(){[this.products,this.movements,this.quotes,this.invoices]=await Promise.all([this.api<Product[]>('products'),this.api<Movement[]>('movements'),this.api<Quote[]>('quotes'),this.api<Invoice[]>('invoices')])}
 async run(action:()=>Promise<void>){this.busy=true;this.error='';this.status='';try{await action()}catch(e){this.error=e instanceof Error?e.message:'Request failed'}finally{this.busy=false}}
 load(){return this.run(()=>this.fetchData())}
 add(){return this.run(async()=>{await this.api('products',{sku:this.sku,name:this.name});this.sku='';this.name='';await this.fetchData();this.status='Product added.'})}
 move(){return this.run(async()=>{if(!this.validQuantity)throw Error('Enter a positive whole quantity');await this.api('movements',{sku:this.selected,kind:this.kind,quantity:this.quantity});this.quantity=1;await this.fetchData();this.status='Stock movement recorded.'})}
}
bootstrapApplication(App).catch(console.error);
