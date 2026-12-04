import { Component, computed, inject, signal, OnInit } from '@angular/core';
import { HttpErrorResponse } from '@angular/common/http';
import { FormsModule } from '@angular/forms';
import { Course, CourseInput, CourseService } from './course.service';

@Component({selector:'app-root', imports:[FormsModule], templateUrl:'./app.component.html'})
export class AppComponent implements OnInit {
  private api = inject(CourseService);
  courses = signal<Course[]>([]); search = signal(''); loading = signal(false); busy = signal(false);
  error = signal(''); notice = signal(''); editing = signal<number|null>(null);
  formOpen = signal(false); pendingDelete = signal<Course|null>(null);
  model: {name:string;code:string;credit:number|null;description:string} = this.blank();
  filtered = computed(() => { const q=this.search().trim().toLowerCase(); return this.courses().filter(c => `${c.name} ${c.code} ${c.description ?? ''}`.toLowerCase().includes(q)); });
  totalCredits = computed(() => this.courses().reduce((sum,c)=>sum+c.credit,0));
  ngOnInit(){ this.load(); }
  private blank(){ return {name:'',code:'',credit:1 as number|null,description:''}; }
  private message(e:HttpErrorResponse){
    if(e.status===0) return 'Cannot connect to the course API. Check the deployment or port forward.';
    const errors=e.error?.errors;
    if(errors && typeof errors==='object') return Object.values(errors).map(String).join(' · ');
    return typeof e.error?.detail==='string' ? e.error.detail : `Request failed (HTTP ${e.status}). Please retry.`;
  }
  load(){ if(this.loading())return; this.loading.set(true); this.error.set(''); this.api.list().subscribe({next:rows=>{this.courses.set(rows);this.loading.set(false);},error:e=>{this.error.set(this.message(e));this.loading.set(false);}}); }
  add(){this.editing.set(null);this.model=this.blank();this.formOpen.set(true);this.error.set('');this.notice.set('');}
  edit(c:Course){this.editing.set(c.idCourse);this.model={name:c.name,code:c.code,credit:c.credit,description:c.description??''};this.formOpen.set(true);this.error.set('');this.notice.set('');}
  close(){if(!this.busy()){this.formOpen.set(false);this.editing.set(null);}}
  save(){
    if(this.busy())return;
    const {name,code,credit,description}=this.model;
    if(!name.trim()||!code.trim()||credit===null||!Number.isInteger(credit)||credit<1||credit>2147483647||[name,code,description].some(v=>v.length>255)){this.error.set('Enter a name, code, valid positive integer credits and at most 255 characters per text field.');return;}
    const data:CourseInput={name:name.trim(),code:code.trim(),credit,description:description.trim()};
    const id=this.editing(); this.busy.set(true);this.error.set('');this.notice.set('');
    (id===null?this.api.create(data):this.api.update(id,data)).subscribe({next:()=>{this.busy.set(false);this.close();this.notice.set(id===null?'Course created.':'Course updated.');this.load();},error:e=>{this.error.set(this.message(e));this.busy.set(false);}});
  }
  askDelete(c:Course){this.pendingDelete.set(c);this.error.set('');this.notice.set('');}
  cancelDelete(){if(!this.busy())this.pendingDelete.set(null);}
  confirmDelete(){const c=this.pendingDelete();if(!c||this.busy())return;this.busy.set(true);this.error.set('');this.api.remove(c.idCourse).subscribe({next:()=>{this.busy.set(false);this.pendingDelete.set(null);this.notice.set('Course deleted.');this.load();},error:e=>{this.busy.set(false);this.pendingDelete.set(null);this.error.set(this.message(e));}});}
}
