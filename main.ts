import { Component } from '@angular/core';
import { bootstrapApplication } from '@angular/platform-browser';
import { FormsModule } from '@angular/forms';
import { DatePipe } from '@angular/common';

type Product = {sku:string;name:string;stock:number};
type Movement = {id:number;sku:string;kind:string;quantity:number;balance:number;recordedAt:string};

@Component({
 selector:'app-root', standalone:true, imports:[FormsModule,DatePipe],
 template:`
 <header><div class="logo">R<span>Retail ERP Community</span></div><span class="tag">Local inventory</span></header>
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
 <footer>Community MVP · Local use only · No authentication</footer>
 </main>`
})
class App {
 products:Product[]=[];movements:Movement[]=[];sku='';name='';selected='';kind:'PURCHASE'|'SALE'='PURCHASE';quantity:number|null=1;query='';busy=false;error='';status='';
 get total(){return this.products.reduce((a,p)=>a+p.stock,0)}
 get low(){return this.products.filter(p=>p.stock<=5).length}
 get filtered(){const q=this.query.trim().toLowerCase();return this.products.filter(p=>(p.sku+' '+p.name).toLowerCase().includes(q))}
 get validQuantity(){return Number.isInteger(this.quantity)&&Number(this.quantity)>0&&Number(this.quantity)<=2147483647}
 ngOnInit(){void this.load()}
 async api<T>(path:string,body?:unknown):Promise<T>{
  const r=await fetch('/api/'+path,body===undefined?{}:{method:'POST',headers:{'Content-Type':'application/json'},body:JSON.stringify(body)});
  if(!r.ok){const p=await r.json().catch(()=>({}));throw Error(p.message||'Request failed ('+r.status+')')}
  return r.json()
 }
 async fetchData(){[this.products,this.movements]=await Promise.all([this.api<Product[]>('products'),this.api<Movement[]>('movements')])}
 async run(action:()=>Promise<void>){this.busy=true;this.error='';this.status='';try{await action()}catch(e){this.error=e instanceof Error?e.message:'Request failed'}finally{this.busy=false}}
 load(){return this.run(()=>this.fetchData())}
 add(){return this.run(async()=>{await this.api('products',{sku:this.sku,name:this.name});this.sku='';this.name='';await this.fetchData();this.status='Product added.'})}
 move(){return this.run(async()=>{if(!this.validQuantity)throw Error('Enter a positive whole quantity');await this.api('movements',{sku:this.selected,kind:this.kind,quantity:this.quantity});this.quantity=1;await this.fetchData();this.status='Stock movement recorded.'})}
}
bootstrapApplication(App).catch(console.error);
